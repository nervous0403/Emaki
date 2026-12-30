package com.emaki.feature.gallery

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.emaki.core.designsystem.components.FolioGalleryCardData
import com.emaki.core.designsystem.components.FolioGalleryCardTag
import com.emaki.core.designsystem.theme.FolioCategory
import com.emaki.core.designsystem.theme.FolioMetaTone
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GallerySummary
import java.util.Locale

@Composable
internal fun GallerySummary.toCardData(
    markers: GalleryMarkers = GalleryMarkers(),
): FolioGalleryCardData {
    val author = uploader?.trim()?.takeIf { it.isNotEmpty() }?.let {
        if (it.startsWith("@")) it else "@$it"
    }
    val pages = pageCount?.takeIf { it > 0 }?.let { stringResource(R.string.gallery_pages_format, it) }
    val metaText = listOfNotNull(author, pages).takeIf { it.isNotEmpty() }?.joinToString(" · ")
    val normalizedTags = tags.map { it.trim().lowercase(Locale.ROOT) }
    val readProgress = markers.readProgress[gid]
    val cardTags = buildList {
        if (gid in markers.downloadedGids) {
            add(FolioGalleryCardTag(stringResource(R.string.gallery_tag_downloaded), FolioMetaTone.Pine))
        }
        if (gid in markers.favoritedGids) {
            add(FolioGalleryCardTag(stringResource(R.string.gallery_tag_favorited), FolioMetaTone.Plum))
        }
        if (readProgress?.isCompleted == true) {
            add(FolioGalleryCardTag(stringResource(R.string.gallery_tag_read_complete), FolioMetaTone.Pine))
        }
        if (normalizedTags.any { it == "language:chinese" || it == "chinese" || it == "中文" }) {
            add(FolioGalleryCardTag(stringResource(R.string.gallery_tag_chinese), FolioMetaTone.Slate))
        }
    }
    return FolioGalleryCardData(
        title = title,
        category = category.toFolioCategory(),
        metaText = metaText,
        rating = rating,
        dateText = shortGalleryDate(postedAt),
        tags = cardTags,
        isPinned = isPinned,
        readProgress = readProgress?.fraction,
        readCompleted = readProgress?.isCompleted == true,
    )
}

internal fun GalleryCategory.toFolioCategory(): FolioCategory? = when (this) {
    GalleryCategory.DOUJINSHI -> FolioCategory.DOUJINSHI
    GalleryCategory.MANGA -> FolioCategory.MANGA
    GalleryCategory.ARTIST_CG -> FolioCategory.ARTIST_CG
    GalleryCategory.GAME_CG -> FolioCategory.GAME_CG
    GalleryCategory.WESTERN -> FolioCategory.WESTERN
    GalleryCategory.NON_H -> FolioCategory.NON_H
    GalleryCategory.IMAGE_SET -> FolioCategory.IMAGE_SET
    GalleryCategory.COSPLAY -> FolioCategory.COSPLAY
    GalleryCategory.ASIAN_PORN -> FolioCategory.ASIAN_PORN
    GalleryCategory.MISC -> FolioCategory.MISC
    GalleryCategory.UNKNOWN -> null
}

private val SHORT_DATE = Regex("\\d{4}-(\\d{2}-\\d{2})")

internal const val DEFAULT_THUMB_ASPECT_RATIO = 3f / 4f

internal fun shortGalleryDate(postedAt: String?): String? {
    val raw = postedAt?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return SHORT_DATE.find(raw)?.groupValues?.get(1) ?: raw.take(10)
}

@StringRes
internal fun GalleryCategory.detailLabelRes(): Int = when (this) {
    GalleryCategory.DOUJINSHI -> R.string.category_doujinshi
    GalleryCategory.MANGA -> R.string.category_manga
    GalleryCategory.ARTIST_CG -> R.string.category_artist_cg
    GalleryCategory.GAME_CG -> R.string.category_game_cg
    GalleryCategory.WESTERN -> R.string.category_western
    GalleryCategory.NON_H -> R.string.category_non_h
    GalleryCategory.IMAGE_SET -> R.string.category_image_set
    GalleryCategory.COSPLAY -> R.string.category_cosplay
    GalleryCategory.ASIAN_PORN -> R.string.category_asian_porn
    GalleryCategory.MISC -> R.string.category_misc
    GalleryCategory.UNKNOWN -> R.string.category_unknown
}

@StringRes
internal fun GalleryCategory.originalLabelRes(): Int = when (this) {
    GalleryCategory.DOUJINSHI -> R.string.category_doujinshi_original
    GalleryCategory.MANGA -> R.string.category_manga_original
    GalleryCategory.ARTIST_CG -> R.string.category_artist_cg_original
    GalleryCategory.GAME_CG -> R.string.category_game_cg_original
    GalleryCategory.WESTERN -> R.string.category_western_original
    GalleryCategory.NON_H -> R.string.category_non_h_original
    GalleryCategory.IMAGE_SET -> R.string.category_image_set_original
    GalleryCategory.COSPLAY -> R.string.category_cosplay_original
    GalleryCategory.ASIAN_PORN -> R.string.category_asian_porn_original
    GalleryCategory.MISC -> R.string.category_misc_original
    GalleryCategory.UNKNOWN -> R.string.category_unknown_original
}

@Composable
internal fun languageDisplay(language: String?): String? {
    val raw = language?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (raw.lowercase(Locale.ROOT) == "chinese" || raw == "中文") {
        stringResource(R.string.gallery_tag_chinese)
    } else {
        raw
    }
}
