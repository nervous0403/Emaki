package com.emaki.app.navigation

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import com.emaki.app.R
import com.emaki.core.designsystem.icons.FolioIcons
import kotlinx.serialization.Serializable

/** Type-safe Navigation 3 destinations for the Emaki shell. */
@Serializable
sealed interface EmakiNavKey : NavKey {
    @Serializable
    data object Gallery : EmakiNavKey

    @Serializable
    data class GalleryDetail(
        val gid: Long,
        val token: String,
        val title: String,
    ) : EmakiNavKey

    @Serializable
    data class Search(val initialQuery: String? = null) : EmakiNavKey

    @Serializable
    data class Reader(
        val gid: Long,
        val token: String,
        val title: String,
        val startPage: Int? = null,
        val requestId: Long? = null,
    ) : EmakiNavKey

    @Serializable
    data class GalleryComments(
        val gid: Long,
        val token: String,
        val title: String,
    ) : EmakiNavKey

    @Serializable
    data class GalleryPreview(
        val gid: Long,
        val token: String,
        val title: String,
    ) : EmakiNavKey

    @Serializable
    data object Subscriptions : EmakiNavKey

    @Serializable
    data object Popular : EmakiNavKey

    @Serializable
    data object TopList : EmakiNavKey

    @Serializable
    data object Favorites : EmakiNavKey

    @Serializable
    data object History : EmakiNavKey

    @Serializable
    data object Bookmarks : EmakiNavKey

    @Serializable
    data object Downloads : EmakiNavKey

    @Serializable
    data object Settings : EmakiNavKey

    @Serializable
    data object Profile : EmakiNavKey

    @Serializable
    data object WebLogin : EmakiNavKey
}

data class EmakiNavItem(
    val key: EmakiNavKey,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
    val testId: String,
)

/** Labeled group of top-level entries in the compact left drawer. */
data class EmakiNavGroup(
    @param:StringRes val labelRes: Int,
    val items: List<EmakiNavItem>,
)

/** Compact left drawer: every top-level destination, grouped as 浏览 / 书库 / 账户. */
val TopLevelNavGroups: List<EmakiNavGroup> = listOf(
    EmakiNavGroup(
        R.string.drawer_group_browse,
        listOf(
            EmakiNavItem(EmakiNavKey.Gallery, R.string.nav_gallery, FolioIcons.Image, "gallery"),
            EmakiNavItem(EmakiNavKey.Subscriptions, R.string.nav_subscriptions, FolioIcons.Rss, "subscriptions"),
            EmakiNavItem(EmakiNavKey.Popular, R.string.nav_popular, FolioIcons.Trending, "popular"),
            EmakiNavItem(EmakiNavKey.TopList, R.string.nav_toplist, FolioIcons.Trophy, "toplist"),
        ),
    ),
    EmakiNavGroup(
        R.string.drawer_group_library,
        listOf(
            EmakiNavItem(EmakiNavKey.Favorites, R.string.nav_favorites, FolioIcons.HeartLine, "favorites"),
            EmakiNavItem(EmakiNavKey.History, R.string.nav_history, FolioIcons.Clock, "history"),
            EmakiNavItem(EmakiNavKey.Bookmarks, R.string.nav_bookmarks, FolioIcons.Bookmark, "bookmarks"),
            EmakiNavItem(EmakiNavKey.Downloads, R.string.nav_downloads, FolioIcons.Download, "downloads"),
        ),
    ),
    EmakiNavGroup(
        R.string.drawer_group_account,
        listOf(
            EmakiNavItem(EmakiNavKey.Settings, R.string.nav_settings, FolioIcons.Gear, "settings"),
            EmakiNavItem(EmakiNavKey.Profile, R.string.nav_profile, FolioIcons.User, "profile"),
        ),
    ),
)

/** Medium / Expanded rail: the same ten top-level entries and order as the drawer. */
val RailNavItems: List<EmakiNavItem> = TopLevelNavGroups.flatMap { it.items }

/** Keys of the ten top-level destinations reachable from the rail or the drawer. */
val TopLevelNavKeys: Set<EmakiNavKey> = TopLevelNavGroups.flatMapTo(mutableSetOf()) { group ->
    group.items.map { it.key }
}

/** Bundle-safe stable key used for Navigation 3 saveable state holders. */
val EmakiNavKey.routeId: String
    get() = when (this) {
        is EmakiNavKey.GalleryDetail -> "gallery_detail_${gid}_$token"
        is EmakiNavKey.Search -> initialQuery?.takeIf { it.isNotBlank() }?.let { "search_${it.hashCode()}" } ?: "search"
        is EmakiNavKey.Reader -> "reader_${gid}_$token"
        is EmakiNavKey.GalleryComments -> "comments_${gid}_$token"
        is EmakiNavKey.GalleryPreview -> "preview_${gid}_$token"
        EmakiNavKey.Gallery -> "gallery"
        EmakiNavKey.Subscriptions -> "subscriptions"
        EmakiNavKey.Popular -> "popular"
        EmakiNavKey.TopList -> "toplist"
        EmakiNavKey.Favorites -> "favorites"
        EmakiNavKey.History -> "history"
        EmakiNavKey.Bookmarks -> "bookmarks"
        EmakiNavKey.Downloads -> "downloads"
        EmakiNavKey.Settings -> "settings"
        EmakiNavKey.Profile -> "profile"
        EmakiNavKey.WebLogin -> "web_login"
    }

@StringRes
fun EmakiNavKey.titleRes(): Int = when (this) {
    is EmakiNavKey.GalleryDetail -> R.string.gallery_detail_title
    is EmakiNavKey.Search -> R.string.nav_search
    is EmakiNavKey.Reader -> R.string.nav_reader
    is EmakiNavKey.GalleryComments -> R.string.nav_comments
    is EmakiNavKey.GalleryPreview -> R.string.nav_preview
    EmakiNavKey.Gallery -> R.string.nav_gallery
    EmakiNavKey.Subscriptions -> R.string.nav_subscriptions
    EmakiNavKey.Popular -> R.string.nav_popular
    EmakiNavKey.TopList -> R.string.nav_toplist
    EmakiNavKey.Favorites -> R.string.nav_favorites
    EmakiNavKey.History -> R.string.nav_history
    EmakiNavKey.Bookmarks -> R.string.nav_bookmarks
    EmakiNavKey.Downloads -> R.string.nav_downloads
    EmakiNavKey.Settings -> R.string.nav_settings
    EmakiNavKey.Profile -> R.string.nav_profile
    EmakiNavKey.WebLogin -> R.string.nav_web_login
}

fun EmakiNavKey.icon(): ImageVector = when (this) {
    is EmakiNavKey.GalleryDetail -> FolioIcons.Image
    is EmakiNavKey.Search -> FolioIcons.Search
    is EmakiNavKey.Reader -> FolioIcons.Book
    is EmakiNavKey.GalleryComments -> FolioIcons.Comment
    is EmakiNavKey.GalleryPreview -> FolioIcons.Eye
    EmakiNavKey.Gallery -> FolioIcons.Image
    EmakiNavKey.Subscriptions -> FolioIcons.Rss
    EmakiNavKey.Popular -> FolioIcons.Trending
    EmakiNavKey.TopList -> FolioIcons.Trophy
    EmakiNavKey.Favorites -> FolioIcons.HeartLine
    EmakiNavKey.History -> FolioIcons.Clock
    EmakiNavKey.Bookmarks -> FolioIcons.Bookmark
    EmakiNavKey.Downloads -> FolioIcons.Download
    EmakiNavKey.Settings -> FolioIcons.Gear
    EmakiNavKey.Profile -> FolioIcons.User
    EmakiNavKey.WebLogin -> FolioIcons.Glob
}
