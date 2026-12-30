package com.emaki.core.parser

import java.net.URLEncoder

private val DATE_JUMP_PATTERN = Regex("(jump=[1-9][ymwd]|seek=\\d{4}-\\d{2}-\\d{2})")

enum class AdvanceSearchFlag(val param: String) {
    SNAME("f_sname"),
    STAGS("f_stags"),
    SDESC("f_sdesc"),
    STORR("f_storr"),
    STO("f_sto"),
    SDT1("f_sdt1"),
    SDT2("f_sdt2"),
    SH("f_sh"),
    SFL("f_sfl"),
    SFU("f_sfu"),
    SFT("f_sft"),
}

data class GallerySearchQuery(
    /** Free-text search or tag keywords (`f_search`), e.g. `female:halo artist:foo`. */
    val keyword: String? = null,
    /** Categories hidden from results; encoded directly as the site's `f_cats` excluded-categories mask. */
    val hiddenCategories: Set<GalleryCategory> = emptySet(),
    val page: Int = 0,
    val advanceFlags: Set<AdvanceSearchFlag> = emptySet(),
    val minRating: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
    /** Date jump parameter (`jump=1d`/`seek=YYYY-MM-DD`) appended to search/list URLs. */
    val dateJump: String? = null,
) {
    init {
        require(page >= 0) { "page must be >= 0" }
        require(minRating == null || minRating in 1..5) { "minRating must be in 1..5" }
        require(pageFrom == null || pageFrom >= 0) { "pageFrom must be >= 0" }
        require(pageTo == null || pageTo >= 0) { "pageTo must be >= 0" }
        require(dateJump == null || DATE_JUMP_PATTERN.matches(dateJump)) {
            "dateJump must be jump=<n><y|m|w|d> or seek=<yyyy-mm-dd>"
        }
    }
}

data class FavoritesQuery(
    /** Favorite folder 0..9; `null` selects all favorites. */
    val folder: Int? = null,
    val keyword: String? = null,
    val order: FavoriteOrder? = null,
    /** Cursor for the next/last page (`gid-timestamp`). */
    val next: String? = null,
    /** Cursor for the previous/first page (`gid-timestamp`). */
    val prev: String? = null,
    /** Date jump parameter (`jump=1d`/`seek=YYYY-MM-DD`) for cursor-paginated favorites. */
    val dateJump: String? = null,
) {
    init {
        require(folder == null || folder in 0..9) { "folder must be in 0..9" }
        require(next == null || prev == null) { "next and prev are mutually exclusive" }
        require(next == null || CURSOR_PATTERN.matches(next)) { "next must be a gid-timestamp cursor" }
        require(prev == null || CURSOR_PATTERN.matches(prev)) { "prev must be a gid-timestamp cursor" }
        require(dateJump == null || DATE_JUMP_PATTERN.matches(dateJump)) {
            "dateJump must be jump=<n><y|m|w|d> or seek=<yyyy-mm-dd>"
        }
    }

    private companion object {
        val CURSOR_PATTERN = Regex("\\d+-\\d+")
    }
}

class GalleryUrlBuilder(baseUrl: String = DEFAULT_BASE_URL) {
    private val normalizedBase: String

    init {
        val trimmed = baseUrl.trim()
        require(trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            "baseUrl must be an absolute http(s) URL"
        }
        normalizedBase = trimmed.trimEnd('/') + "/"
    }

    fun home(page: Int = 0): String = search(GallerySearchQuery(page = page))

    fun search(query: GallerySearchQuery): String =
        normalizedBase + paramsSuffix(listParams(query))

    fun watched(query: GallerySearchQuery = GallerySearchQuery()): String =
        normalizedBase + "watched" + paramsSuffix(listParams(query))

    fun popular(page: Int = 0): String {
        require(page >= 0) { "page must be >= 0" }
        return normalizedBase + "popular" + if (page > 0) "?page=$page" else ""
    }

    fun favorites(query: FavoritesQuery = FavoritesQuery()): String {
        val params = ArrayList<String>()
        query.folder?.let { params += "favcat=$it" }
        query.keyword?.trim()?.takeIf { it.isNotEmpty() }?.let { params += "f_search=${encode(it)}" }
        query.order?.let { params += "inline_set=fs_${it.param}" }
        query.next?.let { params += "next=$it" }
        query.prev?.let { params += "prev=$it" }
        query.dateJump?.let { params += it }
        return normalizedBase + "favorites.php" + paramsSuffix(params)
    }

    fun topLists(): String = normalizedBase + "toplist.php"

    fun topList(topListId: Int, page: Int = 0): String {
        require(topListId > 0) { "topListId must be > 0" }
        require(page in 0..TOP_LIST_MAX_PAGE) { "page must be in 0..$TOP_LIST_MAX_PAGE" }
        val params = ArrayList<String>()
        params += "tl=$topListId"
        if (page > 0) params += "p=$page"
        return normalizedBase + "toplist.php?" + params.joinToString("&")
    }

    fun tag(tag: String, page: Int = 0): String {
        val trimmed = tag.trim()
        require(trimmed.isNotEmpty()) { "tag must not be blank" }
        require(page >= 0) { "page must be >= 0" }
        val suffix = if (page > 0) "/$page" else ""
        return "${normalizedBase}tag/${encode(trimmed)}$suffix"
    }

    fun galleryDetail(
        gid: Long,
        token: String,
        previewPage: Int = 0,
        allComments: Boolean = false,
    ): String {
        require(gid > 0) { "gid must be > 0" }
        val cleanToken = requireToken(token)
        require(previewPage >= 0) { "previewPage must be >= 0" }
        val params = ArrayList<String>()
        if (previewPage > 0) params += "p=$previewPage"
        if (allComments) params += "hc=1"
        return "${normalizedBase}g/$gid/${encode(cleanToken)}/${paramsSuffix(params)}"
    }

    /** Reader showpage URL for one gallery page (`/s/<pageToken>/<gid>-<pageNumber>`). */
    fun showPage(gid: Long, pageToken: String, pageNumber: Int): String {
        require(gid > 0) { "gid must be > 0" }
        val cleanToken = pageToken.trim()
        require(PAGE_TOKEN_PATTERN.matches(cleanToken)) {
            "pageToken must be a 10-character hex string"
        }
        require(pageNumber >= 1) { "pageNumber must be >= 1" }
        return "${normalizedBase}s/$cleanToken/$gid-$pageNumber"
    }

    fun archive(gid: Long, token: String, resolution: String? = null): String {
        require(gid > 0) { "gid must be > 0" }
        val cleanToken = requireToken(token)
        require(resolution == null || ARCHIVE_RESOLUTION_PATTERN.matches(resolution)) {
            "resolution must be 'org' or a numeric height"
        }
        val suffix = resolution?.let { "&or=${encode(it)}" }.orEmpty()
        return "${normalizedBase}archiver.php?gid=$gid&token=${encode(cleanToken)}$suffix"
    }

    fun torrents(gid: Long, token: String): String {
        require(gid > 0) { "gid must be > 0" }
        val cleanToken = requireToken(token)
        return "${normalizedBase}gallerytorrents.php?gid=$gid&t=${encode(cleanToken)}"
    }

    /** Favorite add/move endpoint used by the gallery detail favorite action. */
    fun favoriteAdd(gid: Long, token: String): String {
        require(gid > 0) { "gid must be > 0" }
        val cleanToken = requireToken(token)
        return "${normalizedBase}gallerypopups.php?gid=$gid&t=${encode(cleanToken)}&act=addfav"
    }

    fun uconfig(): String = "${normalizedBase}uconfig.php"

    fun myTags(): String = "${normalizedBase}mytags"

    fun apiUrl(): String = DEFAULT_API_URL

    fun tagSuggestForm(keyword: String): Map<String, String> {
        val trimmed = keyword.trim()
        require(trimmed.isNotEmpty()) { "keyword must not be blank" }
        return linkedMapOf("method" to "tagsuggest", "text" to trimmed)
    }

    private fun listParams(query: GallerySearchQuery): List<String> {
        val params = ArrayList<String>()
        val hiddenMask = query.hiddenCategories
            .filter { it != GalleryCategory.UNKNOWN }
            .fold(0) { acc, category -> acc or category.bit }
        if (hiddenMask != 0) {
            params += "f_cats=$hiddenMask"
        }
        query.keyword?.trim()?.takeIf { it.isNotEmpty() }?.let { params += "f_search=${encode(it)}" }
        if (query.page > 0) params += "page=${query.page}"
        query.dateJump?.let { params += it }
        val advanceActive = query.advanceFlags.isNotEmpty() || query.minRating != null ||
            query.pageFrom != null || query.pageTo != null
        if (advanceActive) {
            params += "advsearch=1"
            for (flag in AdvanceSearchFlag.entries) {
                if (flag in query.advanceFlags) params += "${flag.param}=on"
            }
            query.minRating?.let { rating ->
                params += "f_sr=on"
                params += "f_srdd=$rating"
            }
            if (query.pageFrom != null || query.pageTo != null) {
                params += "f_sp=on"
                params += "f_spf=${query.pageFrom ?: ""}"
                params += "f_spt=${query.pageTo ?: ""}"
            }
        }
        return params
    }

    private fun paramsSuffix(params: List<String>): String =
        if (params.isEmpty()) "" else "?" + params.joinToString("&")

    private fun requireToken(token: String): String {
        val cleanToken = token.trim()
        require(cleanToken.isNotEmpty() && cleanToken.none { it == '/' || it == '?' || it == '#' || it.isWhitespace() }) {
            "token must be a non-empty path segment"
        }
        return cleanToken
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        const val DEFAULT_BASE_URL = "https://e-hentai.org/"
        const val DEFAULT_API_URL = "https://api.e-hentai.org/api.php"
        const val TOP_LIST_MAX_PAGE = 199
        private val ARCHIVE_RESOLUTION_PATTERN = Regex("^(org|[0-9]{1,4})$")
        private val PAGE_TOKEN_PATTERN = Regex("[0-9a-fA-F]{10}")
    }
}
