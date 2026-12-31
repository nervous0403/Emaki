package com.emaki.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** User-data table: reading history with per-gallery progress. Never cleared by cache cleanup. */
@Entity(
    tableName = "history_entries",
    indices = [
        Index(value = ["last_read_at"], name = "index_history_entries_last_read_at"),
    ],
)
data class HistoryEntryEntity(
    @PrimaryKey val gid: Long,
    val token: String? = null,
    val title: String? = null,
    @ColumnInfo(name = "title_jpn") val titleJpn: String? = null,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    val rating: Double? = null,
    val language: String? = null,
    @ColumnInfo(name = "read_page") val readPage: Int = 0,
    @ColumnInfo(name = "total_pages") val totalPages: Int = 0,
    @ColumnInfo(name = "last_read_at") val lastReadAt: Long,
)

/** User-data table: per-page local reading bookmarks keyed by `(gid, 1-based page)`. */
@Entity(
    tableName = "bookmarks",
    primaryKeys = ["gid", "page"],
    indices = [
        Index(value = ["created_at"], name = "index_bookmarks_created_at"),
    ],
)
data class BookmarkEntity(
    val gid: Long,
    val page: Int = 1,
    val token: String? = null,
    val title: String? = null,
    @ColumnInfo(name = "title_jpn") val titleJpn: String? = null,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    val rating: Double? = null,
    val language: String? = null,
    val note: String? = null,
    val color: String = "PRIMARY",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** User-data table: mirror of the site's ten favorite folders (index 0..9). */
@Entity(tableName = "favorite_folders")
data class FavoriteFolderEntity(
    @PrimaryKey
    @ColumnInfo(name = "folder_index")
    val folderIndex: Int,
    val name: String,
    @ColumnInfo(name = "gallery_count") val galleryCount: Int = 0,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * User-data table: mirror of remote favorites. Removing a folder moves its galleries back to the
 * site's default folder 0 instead of deleting them.
 */
@Entity(
    tableName = "favorite_galleries",
    primaryKeys = ["gid", "token"],
    foreignKeys = [
        ForeignKey(
            entity = FavoriteFolderEntity::class,
            parentColumns = ["folder_index"],
            childColumns = ["folder_index"],
            onDelete = ForeignKey.SET_DEFAULT,
        ),
    ],
    indices = [
        Index(value = ["folder_index"], name = "index_favorite_galleries_folder_index"),
        Index(value = ["synced_at"], name = "index_favorite_galleries_synced_at"),
    ],
)
data class FavoriteGalleryEntity(
    val gid: Long,
    val token: String,
    @ColumnInfo(name = "folder_index", defaultValue = "0") val folderIndex: Int = 0,
    val title: String,
    @ColumnInfo(name = "title_jpn") val titleJpn: String? = null,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    @ColumnInfo(name = "page_count") val pageCount: Int? = null,
    val rating: Double? = null,
    @ColumnInfo(name = "tags_json") val tagsJson: String? = null,
    @ColumnInfo(name = "favorited_at") val favoritedAt: Long? = null,
    @ColumnInfo(name = "synced_at") val syncedAt: Long,
    @ColumnInfo(name = "pending_sync") val pendingSync: Boolean = false,
)

/**
 * User-data table: device-local favorite folders. Unlike the site's 10 slots these are unlimited
 * and never synced; the default folder is seeded on creation and migration.
 */
@Entity(tableName = "local_favorite_folders")
data class LocalFavoriteFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    companion object {
        const val DEFAULT_ID = 1L
        const val DEFAULT_NAME = "本地收藏夹"
    }
}

/** User-data table: galleries saved in device-local favorite folders (one folder per gallery). */
@Entity(
    tableName = "local_favorite_galleries",
    indices = [
        Index(value = ["folder_id"], name = "index_local_favorite_galleries_folder_id"),
        Index(value = ["favorited_at"], name = "index_local_favorite_galleries_favorited_at"),
    ],
)
data class LocalFavoriteGalleryEntity(
    @PrimaryKey val gid: Long,
    val token: String,
    @ColumnInfo(name = "folder_id") val folderId: Long,
    val title: String,
    @ColumnInfo(name = "title_jpn") val titleJpn: String? = null,
    val category: String = "UNKNOWN",
    val uploader: String? = null,
    @ColumnInfo(name = "posted_at") val postedAt: String? = null,
    @ColumnInfo(name = "thumb_url") val thumbUrl: String? = null,
    @ColumnInfo(name = "page_count") val pageCount: Int? = null,
    val rating: Double? = null,
    @ColumnInfo(name = "tags_json") val tagsJson: String? = null,
    @ColumnInfo(name = "favorited_at") val favoritedAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** User-data table: watched tags backing the subscriptions feed. */
@Entity(
    tableName = "subscriptions",
    primaryKeys = ["namespace", "tag"],
    indices = [
        Index(value = ["updated_at"], name = "index_subscriptions_updated_at"),
    ],
)
data class SubscriptionEntity(
    val namespace: String = "",
    val tag: String,
    @ColumnInfo(name = "site_tag_id") val siteTagId: Long? = null,
    val name: String,
    val weight: Int = 0,
    val color: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** User-data table: uploaders hidden from lists and detail. */
@Entity(tableName = "uploader_blocks")
data class UploaderBlockEntity(
    @PrimaryKey val uploader: String,
    val reason: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
