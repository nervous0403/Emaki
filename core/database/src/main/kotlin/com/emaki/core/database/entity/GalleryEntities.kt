package com.emaki.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

/**
 * Cache of gallery list cards. Composite primary key mirrors the site's `gid` + `token` identity.
 * Cache-class table: cleared by [com.emaki.core.database.dao.MaintenanceDao.clearCache].
 */
@Entity(
    tableName = "gallery_summaries",
    primaryKeys = ["gid", "token"],
    indices = [
        Index(value = ["cached_at"], name = "index_gallery_summaries_cached_at"),
    ],
)
data class GallerySummaryEntity(
    val gid: Long,
    val token: String,
    val title: String,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "page_count") val pageCount: Int? = null,
    val rating: Double? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    @ColumnInfo(name = "thumb_width") val thumbWidth: Int? = null,
    @ColumnInfo(name = "thumb_height") val thumbHeight: Int? = null,
    @ColumnInfo(name = "tags_json") val tagsJson: String? = null,
    @ColumnInfo(name = "cached_at") val cachedAt: Long,
)

/**
 * Cache of gallery detail basic fields. Preview items, comments and API credentials are not
 * persisted here (detail always refreshes rating/comments/preview).
 */
@Entity(
    tableName = "gallery_details",
    primaryKeys = ["gid", "token"],
    indices = [
        Index(value = ["cached_at"], name = "index_gallery_details_cached_at"),
    ],
)
data class GalleryDetailEntity(
    val gid: Long,
    val token: String,
    val title: String,
    @ColumnInfo(name = "title_jpn") val titleJpn: String? = null,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "parent_url") val parentUrl: String? = null,
    val visible: String? = null,
    val language: String? = null,
    @ColumnInfo(name = "file_size") val fileSize: String? = null,
    @ColumnInfo(name = "page_count") val pageCount: Int? = null,
    @ColumnInfo(name = "favorite_count") val favoriteCount: Int? = null,
    val rating: Double? = null,
    @ColumnInfo(name = "rating_count") val ratingCount: Int? = null,
    @ColumnInfo(name = "is_favorited") val isFavorited: Boolean = false,
    @ColumnInfo(name = "favorite_name") val favoriteName: String? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    @ColumnInfo(name = "tags_json") val tagsJson: String? = null,
    @ColumnInfo(name = "preview_pages") val previewPages: Int? = null,
    @ColumnInfo(name = "cached_at") val cachedAt: Long,
)
