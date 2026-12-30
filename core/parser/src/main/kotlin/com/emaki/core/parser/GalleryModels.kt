package com.emaki.core.parser

/** Category bit values follow the site's `cat_<bit>` / `f_cats` mask (1 = Misc … 512 = Western). */
enum class GalleryCategory(val siteText: String, val bit: Int) {
    DOUJINSHI("Doujinshi", 0x002),
    MANGA("Manga", 0x004),
    ARTIST_CG("Artist CG", 0x008),
    GAME_CG("Game CG", 0x010),
    WESTERN("Western", 0x200),
    NON_H("Non-H", 0x100),
    IMAGE_SET("Image Set", 0x020),
    COSPLAY("Cosplay", 0x040),
    ASIAN_PORN("Asian Porn", 0x080),
    MISC("Misc", 0x001),
    UNKNOWN("Unknown", 0x400),
    ;

    companion object {
        fun fromSiteText(text: String?): GalleryCategory {
            val normalized = text?.trim().orEmpty()
            if (normalized.isEmpty()) return UNKNOWN
            return entries.firstOrNull { it.siteText.equals(normalized, ignoreCase = true) } ?: UNKNOWN
        }
    }
}

data class GallerySummary(
    val gid: Long,
    val token: String,
    val title: String,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val pageCount: Int? = null,
    val rating: Double? = null,
    val thumbUrl: String? = null,
    val thumbWidth: Int? = null,
    val thumbHeight: Int? = null,
    val tags: List<String> = emptyList(),
    val isPinned: Boolean = false,
)

data class GalleryListPage(
    val galleries: List<GallerySummary>,
    val pagination: PageInfo = PageInfo(),
    val resultCount: String? = null,
)

data class GalleryTagGroup(
    val namespace: String,
    val tags: List<String>,
)

data class GalleryDetailDto(
    val gid: Long,
    val token: String,
    val title: String,
    val titleJpn: String? = null,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val parentUrl: String? = null,
    val visible: String? = null,
    val language: String? = null,
    val fileSize: String? = null,
    val pageCount: Int? = null,
    val favoriteCount: Int? = null,
    val rating: Double? = null,
    val ratingCount: Int? = null,
    val isFavorited: Boolean = false,
    val favoriteName: String? = null,
    val thumbUrl: String? = null,
    val tags: List<GalleryTagGroup> = emptyList(),
    val previewPages: Int? = null,
    val preview: GalleryPreviewDto? = null,
    val apiUid: Long? = null,
    val apiKey: String? = null,
) {
    val simpleTags: List<String>
        get() = tags.flatMap { group -> group.tags.map { "${group.namespace}:$it" } }
}

enum class PreviewMode {
    NORMAL,
    LARGE,
}

data class GalleryPreviewItem(
    val pageNumber: Int,
    val pageUrl: String,
    val imageUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val xOffset: Int = 0,
    val yOffset: Int = 0,
    val title: String? = null,
)

data class GalleryPreviewDto(
    val items: List<GalleryPreviewItem>,
    val mode: PreviewMode = PreviewMode.NORMAL,
    val pagination: PageInfo = PageInfo(),
)

data class GalleryCommentDto(
    val id: Long,
    val user: String,
    val postedAt: String,
    val postedAtMillis: Long? = null,
    val contentHtml: String,
    val contentText: String,
    val score: Int = 0,
    val isUploaderComment: Boolean = false,
    val voteUpAble: Boolean = false,
    val voteUpEd: Boolean = false,
    val voteDownAble: Boolean = false,
    val voteDownEd: Boolean = false,
    val voteState: String? = null,
    val editable: Boolean = false,
    val lastEditedAt: String? = null,
    val lastEditedAtMillis: Long? = null,
)

data class GalleryCommentsPage(
    val comments: List<GalleryCommentDto>,
    val hasMore: Boolean = false,
)
