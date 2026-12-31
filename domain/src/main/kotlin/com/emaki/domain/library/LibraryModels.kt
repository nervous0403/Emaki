package com.emaki.domain.library

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.PageInfo
import kotlinx.coroutines.flow.Flow

enum class FavoriteOrder {
    PUBLISHED,
    FAVORITED,
}

data class FavoriteFolder(
    val index: Int,
    val name: String,
    val count: Int,
    val updatedAt: Long = 0L,
    val isLocal: Boolean = false,
) {
    val localId: Long?
        get() = if (isLocal) (-index).toLong() else null
}

/**
 * Site favorite folders are fixed slots 0..9; local favorite folders are stored on-device and use
 * negative selection keys derived from their local row id. Local slots are not limited in count.
 */
object FavoriteFolderRules {
    const val MAX_NAME_LENGTH = 20
    const val SLOT_COUNT = 10
    const val DEFAULT_LOCAL_NAME = "本地收藏夹"

    fun normalizeName(raw: String): String = raw.trim()

    fun isValidName(raw: String): Boolean {
        val name = normalizeName(raw)
        return name.isNotEmpty() && name.length <= MAX_NAME_LENGTH
    }

    fun isLocalKey(folderIndex: Int): Boolean = folderIndex < 0

    fun isOnlineSlot(folderIndex: Int): Boolean = folderIndex in 0 until SLOT_COUNT

    fun isSelectableKey(folderIndex: Int): Boolean = isOnlineSlot(folderIndex) || isLocalKey(folderIndex)

    fun localKey(localId: Long): Int = -localId.toInt()

    fun localIdOf(folderIndex: Int): Long? = if (isLocalKey(folderIndex)) -folderIndex.toLong() else null

    /** Local folders first (in creation order), then online slots 0..9. */
    fun sortForDisplay(folders: List<FavoriteFolder>): List<FavoriteFolder> =
        folders.sortedWith(
            compareBy<FavoriteFolder>({ if (it.isLocal) 0 else 1 }, { if (it.isLocal) -it.index else it.index }),
        )
}

data class FavoritesPage(
    val folders: List<FavoriteFolder>,
    val selectedFolder: Int? = null,
    val order: FavoriteOrder? = null,
    val galleries: List<GallerySummary> = emptyList(),
    val pagination: PageInfo = PageInfo(),
    val resultCount: String? = null,
    val nextCursor: String? = null,
    val prevCursor: String? = null,
)

data class HistoryEntry(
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
    val lastReadAt: Long,
) {
    /** A gallery counts as finished only when the total page count is known and reached. */
    val isCompleted: Boolean
        get() = totalPages > 0 && readPage.coerceAtLeast(0) >= totalPages

    val progressFraction: Float
        get() = if (totalPages <= 0) {
            0f
        } else {
            readPage.coerceIn(0, totalPages).toFloat() / totalPages
        }
}

/** Latest reader position for one gallery; metadata fields are optional and merged on write. */
data class ReadingProgress(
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
    val readPage: Int,
    val totalPages: Int = 0,
) {
    val normalizedReadPage: Int
        get() = if (totalPages > 0) readPage.coerceIn(0, totalPages) else readPage.coerceAtLeast(0)

    val isCompleted: Boolean
        get() = totalPages > 0 && normalizedReadPage >= totalPages

    val progressFraction: Float
        get() = if (totalPages <= 0) 0f else normalizedReadPage.toFloat() / totalPages
}

/** Per-page local bookmark colors; stored by enum name in Room and backups. */
enum class BookmarkColor {
    PRIMARY,
    AMBER,
    PINE,
    SLATE,
    PLUM,
    ;

    companion object {
        val Default = PRIMARY

        fun fromStorage(raw: String?): BookmarkColor =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: Default
    }
}

object BookmarkRules {
    const val MAX_NOTE_LENGTH = 200

    /** Trims the note and turns blank input into `null` (no note). */
    fun normalizeNote(raw: String?): String? =
        raw?.trim()?.take(MAX_NOTE_LENGTH)?.takeIf { it.isNotEmpty() }
}

/** Local page bookmark; [page] is 1-based and `(gid, page)` identifies one bookmark. */
data class Bookmark(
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
    val page: Int = 1,
    val color: BookmarkColor = BookmarkColor.Default,
    val note: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

data class SubscriptionTag(
    val namespace: String = "",
    val tag: String,
    val siteTagId: Long? = null,
    val name: String,
    val weight: Int = 0,
    val color: String? = null,
    val updatedAt: Long = 0L,
)

/** Site My Tags requires a non-empty full tag name (`namespace:tag`); trimmed to 100 chars max. */
object SubscriptionTagRules {
    const val MAX_NAME_LENGTH = 100

    fun normalizeName(raw: String): String = raw.trim()

    fun isValidName(raw: String): Boolean {
        val name = normalizeName(raw)
        return name.isNotEmpty() && name.length <= MAX_NAME_LENGTH
    }
}

data class SubscriptionsPage(
    val galleries: List<GallerySummary> = emptyList(),
    val pagination: PageInfo = PageInfo(),
    val hasWatchedTags: Boolean = true,
    val resultCount: String? = null,
)

/**
 * Favorites repository covering the cloud favorites mirror plus device-local favorite folders.
 * [refreshFavorites] is an online operation that updates the Room mirror and returns the remote
 * page; local mirror reads stay available offline. [addFavorite] performs the site write through
 * the favorite popup endpoint (folder 0..9, optional note ≤ 250 chars). [modifyFavorites] moves or
 * removes selected galleries in bulk, [removeFavorite] removes one gallery via the popup endpoint
 * and [renameFolder] changes a favorite folder name through the site's full `uconfig` form (negative
 * keys target local folders). Online mutations are online-only: offline calls return
 * [com.emaki.core.common.result.AppError.Offline] and leave the local mirror untouched. Local
 * folder mutations are device-only and never touch the network.
 */
interface FavoritesRepository {
    /** Online slots plus local folders; local entries use negative keys and `isLocal = true`. */
    fun observeFolders(): Flow<List<FavoriteFolder>>

    /**
     * Online mirror rows for [folderIndex] slot (or all online rows when null). Negative keys read
     * the matching local folder's galleries.
     */
    fun observeFavorites(folderIndex: Int? = null, limit: Int = 50): Flow<List<GallerySummary>>

    /** Folder name of the local folder containing [gid], or null when it is not locally favorited. */
    fun observeLocalFavorite(gid: Long): Flow<String?>

    suspend fun refreshFavorites(
        folderIndex: Int? = null,
        order: FavoriteOrder = FavoriteOrder.FAVORITED,
        keyword: String? = null,
        nextCursor: String? = null,
        dateJump: String? = null,
    ): AppResult<FavoritesPage>

    suspend fun addFavorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        note: String? = null,
        summary: GallerySummary? = null,
    ): AppResult<Unit>

    /** Adds or moves a gallery into a local folder (negative selection key); works offline. */
    suspend fun addLocalFavorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        summary: GallerySummary? = null,
    ): AppResult<Unit>

    /** Removes one gallery from local favorites; works offline. */
    suspend fun removeLocalFavorite(gid: Long): AppResult<Unit>

    /** Moves [gids] into local [targetFolder] or removes them from local favorites when null. */
    suspend fun modifyLocalFavorites(
        gids: List<Long>,
        targetFolder: Int? = null,
    ): AppResult<Unit>

    /** Creates a new local favorite folder (trimmed, 1..20 chars); works offline. */
    suspend fun createLocalFolder(name: String): AppResult<FavoriteFolder>

    /** Moves [gids] into [targetFolder] (0..9) or removes them when [targetFolder] is null. */
    suspend fun modifyFavorites(
        folderIndex: Int?,
        gids: List<Long>,
        targetFolder: Int?,
    ): AppResult<Unit>

    /** Removes a single favorite from all folders via the favorite popup (`favdel`). */
    suspend fun removeFavorite(gid: Long, token: String): AppResult<Unit>

    /** Renames an online slot 0..9 or a local folder (negative key); trimmed, 1..20 chars. */
    suspend fun renameFolder(folderIndex: Int, name: String): AppResult<Unit>
}

/** Locally blocked uploaders; filtering is applied when gallery lists refresh. */
interface UploaderBlockRepository {
    fun observeBlocked(): Flow<List<String>>

    suspend fun block(uploader: String): AppResult<Unit>

    suspend fun unblock(uploader: String): AppResult<Unit>
}

/** Local reading history backed by Room; works fully offline. */
interface HistoryRepository {
    fun observeAll(): Flow<List<HistoryEntry>>

    suspend fun get(gid: Long): AppResult<HistoryEntry?>

    /** Upserts an entry as-is; implementations enforce the history capacity limit. */
    suspend fun save(entry: HistoryEntry): AppResult<Unit>

    /**
     * Merges the latest reader position into history: missing metadata is kept from the existing
     * entry, [ReadingProgress.readPage] is clamped, the timestamp comes from the injected clock
     * and the oldest entries are trimmed beyond the capacity limit. Returns the persisted entry.
     */
    suspend fun recordProgress(progress: ReadingProgress): AppResult<HistoryEntry>

    suspend fun remove(gid: Long): AppResult<Boolean>

    suspend fun clear(): AppResult<Unit>
}

/**
 * Buffers high-frequency page turns and persists the latest position per gallery after a
 * debounce window; [flush] writes everything immediately (reader exit / background).
 */
interface ReadingProgressRecorder {
    suspend fun record(progress: ReadingProgress)

    suspend fun flush(): AppResult<Unit>
}

/** Local bookmarks backed by Room; never synced to the remote favorite folders. */
interface BookmarksRepository {
    fun observeAll(): Flow<List<Bookmark>>

    suspend fun get(gid: Long, page: Int): AppResult<Bookmark?>

    suspend fun save(bookmark: Bookmark): AppResult<Unit>

    suspend fun remove(gid: Long, page: Int): AppResult<Boolean>

    suspend fun clear(): AppResult<Unit>
}

/**
 * Watched tags mirror and watched-gallery feed. Tag mutations (`addWatchedTag`/`removeWatchedTag`)
 * post to the site's My Tags form; they are online-only and update the Room mirror from the
 * returned page.
 */
interface SubscriptionsRepository {
    fun observeTags(): Flow<List<SubscriptionTag>>

    suspend fun refreshTags(): AppResult<List<SubscriptionTag>>

    /** Adds a watched tag through the My Tags form; online-only and returns the updated mirror. */
    suspend fun addWatchedTag(tagName: String): AppResult<List<SubscriptionTag>>

    /** Removes a watched tag from My Tags (unsubscribe); online-only and returns the updated mirror. */
    suspend fun removeWatchedTag(tag: SubscriptionTag): AppResult<List<SubscriptionTag>>

    suspend fun refreshWatched(page: Int = 0): AppResult<SubscriptionsPage>
}
